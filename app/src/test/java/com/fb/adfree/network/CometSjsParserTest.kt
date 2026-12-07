package com.fb.adfree.network

import com.fb.adfree.ai.LocalAiAdFilter
import com.fb.adfree.ai.OnDeviceAdClassifier
import com.fb.adfree.data.DeviceIdentityStore
import com.fb.adfree.data.DiskCacheStore
import com.fb.adfree.data.FacebookRepository
import com.fb.adfree.data.FileSessionStore
import com.fb.adfree.domain.AuthSession
import com.fb.adfree.domain.UserProfile
import kotlinx.coroutines.test.runTest
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CometSjsParserTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private fun buildRealistic2026CometHomeHtml(): String {
        return """
            <!DOCTYPE html>
            <html lang="vi">
            <head><title>Facebook</title></head>
            <body>
            <script type="application/json" data-sjs>
            {"require":[["ServerJS","handle",null,[{"define":[["CurrentUserInitialData",[],{"ACCOUNT_ID":"100088431777721","USER_ID":"100088431777721","NAME":"Nguy\u1ec5n V\u0103n Minh","SHORT_NAME":"Minh","IS_BUSINESS_PERSON_ACCOUNT":false,"EXTRA_NESTED":{"exp_a":1,"exp_b":{"flag":true}},"APP_ID":"2220391788200892"},270]]}]]]}
            </script>
            <script type="application/json" data-sjs>
            {
              "require": [
                [
                  "ScheduledServerJS",
                  "handle",
                  null,
                  [
                    {
                      "__bbox": {
                        "require": [
                          [
                            "RelayPrefetchedStreamCache",
                            "next",
                            [],
                            [
                              "adp_CometModernHomeFeedQueryRelayPreloader",
                              {
                                "__bbox": {
                                  "complete": true,
                                  "result": {
                                    "data": {
                                      "viewer": {
                                        "actor": {
                                          "__typename": "User",
                                          "id": "100088431777721",
                                          "name": "Nguyễn Văn Minh",
                                          "profile_picture": {
                                            "uri": "https://scontent.xx.fbcdn.net/v/viewer_avatar.jpg"
                                          },
                                          "profile_status_text": {
                                            "text": "Kỹ sư Android · Yêu thích công nghệ"
                                          },
                                          "friends": {
                                            "count": 482
                                          }
                                        },
                                        "stories_tray": {
                                          "edges": [
                                            {
                                              "node": {
                                                "__typename": "UnifiedStoryBucket",
                                                "id": "bucket_friend_1",
                                                "story_bucket_owner": {
                                                  "id": "1000991122",
                                                  "name": "Thu Hà"
                                                },
                                                "preview_image": {
                                                  "uri": "https://scontent.xx.fbcdn.net/v/story_preview_1.jpg"
                                                }
                                              }
                                            }
                                          ]
                                        },
                                        "news_feed": {
                                          "edges": [
                                            {
                                              "node": {
                                                "__typename": "Story",
                                                "id": "UzpfSTEwMDAxOrganicPost1",
                                                "comet_sections": {
                                                  "context_layout": {
                                                    "story": {
                                                      "comet_sections": {
                                                        "actor_photo": {
                                                          "story": {
                                                            "actors": [
                                                              {
                                                                "__typename": "User",
                                                                "id": "1000555666",
                                                                "name": "Trần Quốc Bảo",
                                                                "profile_picture": {
                                                                  "uri": "https://scontent.xx.fbcdn.net/v/bao_avatar.jpg"
                                                                }
                                                              }
                                                            ]
                                                          }
                                                        },
                                                        "title": {
                                                          "story": {
                                                            "to": {
                                                              "__typename": "Group",
                                                              "id": "9988776655",
                                                              "name": "Cộng đồng Kotlin Android Việt Nam"
                                                            }
                                                          }
                                                        },
                                                        "metadata": [
                                                          {
                                                            "__typename": "CometFeedStoryMinimizedTimestampStrategy",
                                                            "story": {
                                                              "creation_time": 1733400000
                                                            }
                                                          }
                                                        ]
                                                      }
                                                    }
                                                  },
                                                  "content": {
                                                    "story": {
                                                      "message": {
                                                        "text": "Cuối tuần chia sẻ kinh nghiệm tối ưu Jetpack Compose mượt 120Hz trên máy thật."
                                                      },
                                                      "attachments": [
                                                        {
                                                          "styles": {
                                                            "attachment": {
                                                              "media": {
                                                                "__typename": "Photo",
                                                                "photo_image": {
                                                                  "uri": "https://scontent.xx.fbcdn.net/v/compose_bench.jpg",
                                                                  "width": 1080,
                                                                  "height": 720
                                                                }
                                                              }
                                                            }
                                                          }
                                                        }
                                                      ]
                                                    }
                                                  },
                                                  "feedback": {
                                                    "story": {
                                                      "feedback_context": {
                                                        "feedback_target_with_context": {
                                                          "comet_ufi_summary_and_actions_renderer": {
                                                            "feedback": {
                                                              "reaction_count": {
                                                                "count": 68
                                                              },
                                                              "share_count": {
                                                                "count": 9
                                                              }
                                                            }
                                                          }
                                                        }
                                                      }
                                                    }
                                                  }
                                                }
                                              }
                                            },
                                            {
                                              "node": {
                                                "__typename": "Story",
                                                "id": "UzpfSTEwMDAxSponsoredAd99",
                                                "comet_sections": {
                                                  "context_layout": {
                                                    "story": {
                                                      "comet_sections": {
                                                        "actor_photo": {
                                                          "story": {
                                                            "actors": [
                                                              {
                                                                "__typename": "User",
                                                                "id": "1000777999",
                                                                "name": "Siêu Sale Chính Hãng"
                                                              }
                                                            ]
                                                          }
                                                        },
                                                        "metadata": [
                                                          {
                                                            "__typename": "CometFeedStorySponsoredLabelStrategy",
                                                            "story": {
                                                              "sponsored_data": {
                                                                "ad_id": "2385999111222",
                                                                "client_token": "ad_tok_comet_2026"
                                                              }
                                                            }
                                                          }
                                                        ]
                                                      }
                                                    }
                                                  },
                                                  "content": {
                                                    "story": {
                                                      "message": {
                                                        "text": "Ưu đãi giảm 60% duy nhất hôm nay, đặt hàng ngay!"
                                                      },
                                                      "attachments": [
                                                        {
                                                          "styles": {
                                                            "attachment": {
                                                              "title_with_entities": {
                                                                "text": "Săn deal chính hãng"
                                                              },
                                                              "action_links": [
                                                                {
                                                                  "title": "Mua ngay",
                                                                  "url": "https://example.shop/deal"
                                                                }
                                                              ]
                                                            }
                                                          }
                                                        }
                                                      ]
                                                    }
                                                  }
                                                }
                                              }
                                            }
                                          ]
                                        }
                                      }
                                    }
                                  }
                                }
                              }
                            ]
                          ]
                        ]
                      }
                    }
                  ]
                ]
              ]
            }
            </script>
            <script type="application/json" data-sjs>
            {"__bbox":{"result":{"data":{"notifications":[{"__typename":"Notification","notif_id":"notif_comet_1","seen_state":"UNSEEN_AND_UNREAD","creation_time":1733400100,"body":{"text":"Thu Hà đã bày tỏ cảm xúc về bài viết của bạn."}}]}}}}
            </script>
            </body>
            </html>
        """.trimIndent()
    }

    @Test
    fun extractsViewerProfileWithNestedCurrentUserJsonAndDeepCometFeedWithAdFiltering() {
        val html = buildRealistic2026CometHomeHtml()

        assertEquals("100088431777721", CometSjsParser.extractCurrentUserId(html))

        val (viewer, bundle) = CometSjsParser.extractProfileAndBundleFromHtml(
            html = html,
            targetUserId = "100088431777721",
            isViewer = true
        )
        assertNotNull(viewer)
        assertEquals("100088431777721", viewer!!.id)
        assertEquals("Nguyễn Văn Minh", viewer.name)
        assertEquals("NM", viewer.avatarInitials)
        assertEquals(482, viewer.friendsCount)
        assertEquals("Kỹ sư Android · Yêu thích công nghệ", viewer.bio)
        assertEquals("https://scontent.xx.fbcdn.net/v/viewer_avatar.jpg", viewer.avatarUrl)

        assertEquals(2, bundle.posts.size)
        val organic = bundle.posts.first { it.id == "UzpfSTEwMDAxOrganicPost1" }
        assertEquals("Trần Quốc Bảo", organic.authorName)
        assertEquals("Cộng đồng Kotlin Android Việt Nam", organic.groupName)
        assertEquals("https://scontent.xx.fbcdn.net/v/compose_bench.jpg", organic.mediaImageUrl)
        assertEquals(68, organic.reactionCounts.values.sum())
        assertFalse(organic.metadata.isSponsored)

        val sponsored = bundle.posts.first { it.id == "UzpfSTEwMDAxSponsoredAd99" }
        assertTrue(sponsored.metadata.isSponsored)
        assertTrue(sponsored.metadata.hasSponsoredData)
        assertEquals("2385999111222", sponsored.metadata.adId)
        assertTrue(sponsored.uiSignals.hasSponsoredBadge)

        // Verify On-device AI Ad Shield blocks the Comet sponsored Story and keeps the organic Story
        val filter = LocalAiAdFilter(OnDeviceAdClassifier.defaultEmbedded())
        val filtered = filter.filterFeedPosts(bundle.posts)
        assertEquals(1, filtered.cleanItems.size)
        assertEquals("UzpfSTEwMDAxOrganicPost1", filtered.cleanItems.single().id)
        assertEquals(2, filtered.stats.totalScanned)
        assertEquals(1, filtered.stats.blockedCount)

        // Stories, Groups, Notifications extracted from the same Comet bundle
        assertEquals(1, bundle.stories.size)
        assertEquals("Thu Hà", bundle.stories.single().authorName)
        assertEquals(1, bundle.groups.size)
        assertEquals("Cộng đồng Kotlin Android Việt Nam", bundle.groups.single().name)
        assertEquals(1, bundle.notifications.size)
        assertTrue(bundle.notifications.single().message.contains("Thu Hà"))
    }

    @Test
    fun cookieOnlyRepositoryRefreshUpgradesStaleFacebookUserProfileAndPopulatesTabs() = runTest {
        val dir = tempFolder.newFolder("cookie_comet_upgrade")
        val server = MockWebServer()
        server.start()
        try {
            val baseUrl = server.url("").toString().trimEnd('/')
            val gateway = RealFacebookGateway(
                apiBaseUrl = baseUrl,
                graphBaseUrl = baseUrl,
                webBaseUrl = baseUrl,
                okHttpClient = OkHttpClient(),
                deviceIdentityStore = DeviceIdentityStore(dir),
                requestPaceDelayMs = 0L
            )
            val sessionStore = FileSessionStore(dir)
            // Simulate existing v1.1.0 saved Cookie session that previously fell back to "Facebook User" ("FU")
            val staleSession = AuthSession.Authenticated(
                userId = "100088431777721",
                accessToken = "",
                cookies = mapOf(
                    "c_user" to "100088431777721",
                    "xs" to "42%3AvalidXsCookie%3A2%3A1733000"
                ),
                viewer = UserProfile(
                    id = "100088431777721",
                    name = "Facebook User",
                    avatarColorHex = 0xFF31A24C,
                    avatarInitials = "FU"
                )
            )
            sessionStore.saveSession(staleSession)

            server.enqueue(MockResponse().setResponseCode(200).setBody(buildRealistic2026CometHomeHtml()))

            val repo = FacebookRepository(
                gateway = gateway,
                sessionStore = sessionStore,
                diskCacheStore = DiskCacheStore(dir)
            )
            assertEquals("Facebook User", repo.viewerProfile.value.name)

            repo.refreshAll()

            // Viewer profile + Vault entry upgraded from "Facebook User" -> "Nguyễn Văn Minh"
            assertEquals("Nguyễn Văn Minh", repo.viewerProfile.value.name)
            assertEquals("NM", repo.viewerProfile.value.avatarInitials)
            assertEquals(482, repo.viewerProfile.value.friendsCount)
            assertEquals("Nguyễn Văn Minh", repo.savedAccounts.value.single().displayName)

            // Feed has organic post, sponsored ad blocked by AI Ad Shield
            assertEquals(1, repo.feedPosts.value.size)
            assertEquals("UzpfSTEwMDAxOrganicPost1", repo.feedPosts.value.single().id)
            assertEquals(1, repo.adShieldStats.value.blockedCount)
            assertTrue(repo.adShieldStats.value.totalScanned >= 2)

            // Stories, Reels fallback, Groups, and Notifications populated in Cookie-only mode!
            assertEquals(1, repo.stories.value.size)
            assertTrue(repo.reels.value.isNotEmpty())
            assertEquals(1, repo.groups.value.size)
            assertEquals(1, repo.notifications.value.size)
        } finally {
            server.shutdown()
        }
    }
}
